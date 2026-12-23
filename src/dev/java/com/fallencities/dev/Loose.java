package com.fallencities.dev;

import com.fallencities.build.Vox;
import java.util.*;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Comprobaciones de lo que cuelga y de lo que se trepa: cables sin enganche, escaleras cortadas y antenas sin apoyo. */
final class Loose {
    /** Trozos de cadena que no tocan nada firme. in = zona generada; los que tocan su borde no cuentan. */
    static String chains(BlockGetter l, Collection<net.minecraft.world.level.chunk.LevelChunk> cs, int floor) {
        Set<BlockPos> all = new HashSet<>(); Set<Long> in = new HashSet<>();
        for (var c : cs) { in.add(c.getPos().toLong()); for (int y = floor; y < c.getHighestSectionPosition() + 16; y++) for (int k = 0; k < 256; k++) { BlockPos q = new BlockPos(c.getPos().getMinBlockX() + (k & 15), y, c.getPos().getMinBlockZ() + (k >> 4)); if (c.getBlockState(q).is(Blocks.CHAIN)) all.add(q); } }
        int parts = 0, bad = 0, edge = 0, cells = all.size(); StringBuilder sb = new StringBuilder();
        while (!all.isEmpty()) {
            BlockPos a = all.iterator().next(); all.remove(a);
            var q = new ArrayDeque<BlockPos>(); q.add(a); boolean ok = false, out = false; int n = 0;
            while (!q.isEmpty()) {
                BlockPos c = q.poll(); n++;
                for (Direction d : Direction.values()) {
                    BlockPos o = c.relative(d);
                    if (all.remove(o)) { q.add(o); continue; }
                    if (!in.contains(new net.minecraft.world.level.ChunkPos(o).toLong())) { out = true; continue; }
                    BlockState s = l.getBlockState(o);
                    ok |= !s.isAir() && !s.is(Blocks.CHAIN) && !s.is(BlockTags.LEAVES) && !s.canBeReplaced() && !s.getCollisionShape(l, o).isEmpty();
                }
            }
            parts++; if (out && !ok) edge++; else if (!ok) { bad++; if (bad < 6) sb.append(' ').append(a.toShortString()).append('x').append(n); }
        }
        return "cadenas " + cells + " en " + parts + " trozos, SIN UNION " + bad + " (al borde " + edge + ")" + sb;
    }

    /** Sube andando y trepando desde la entrada: hasta dónde llega y qué pisos de rejilla alcanza. */
    static String climb(BlockGetter l, BlockPos from, int x, int g, int z, int h) {
        Set<BlockPos> seen = new HashSet<>(); var q = new ArrayDeque<BlockPos>(); q.add(from); seen.add(from);
        TreeSet<Integer> floors = new TreeSet<>(), got = new TreeSet<>(); int top = 0;
        for (int y = g + 4; y < g + h; y++) { int n = 0; for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) if (BuiltInRegistries.BLOCK.getKey(l.getBlockState(new BlockPos(x + a, y, z + b)).getBlock()).getPath().endsWith("catwalk")) n++; if (n > 5) floors.add(y - g); }
        while (!q.isEmpty()) {
            BlockPos c = q.poll();
            if (Math.abs(c.getX() - x) < 5 && Math.abs(c.getZ() - z) < 5) { if (lad(l, c)) top = Math.max(top, c.getY() - g); else if (floors.contains(c.getY() - 1 - g)) got.add(c.getY() - 1 - g); }
            for (Direction d : Direction.values()) for (int dy = d.getAxis() == Direction.Axis.Y ? 0 : -3; dy <= (d.getAxis() == Direction.Axis.Y ? 0 : 1); dy++) {
                BlockPos o = c.relative(d).above(dy);
                if (Math.abs(o.getX() - x) > 26 || Math.abs(o.getZ() - z) > 26 || seen.contains(o) || !free(l, o) || !free(l, o.above())) continue;
                if (d.getAxis() == Direction.Axis.Y && !lad(l, o) && !(d == Direction.UP && lad(l, c)) || dy > 0 && !free(l, c.above(2))) continue;
                boolean ok = true; for (int t = dy; t < 0; t++) ok &= free(l, o.above(1 - t));
                if (!ok || !lad(l, o) && free(l, o.below()) && !lad(l, o.below())) continue;
                seen.add(o); q.add(o);
            }
        }
        return "a pie y trepando: escalera hasta " + top + " de " + h + ", pisos " + floors + " alcanzados " + got + (got.equals(floors) ? " TODOS" : " FALTAN");
    }

    private static boolean lad(BlockGetter l, BlockPos p) { return l.getBlockState(p).is(BlockTags.CLIMBABLE); }

    private static boolean free(BlockGetter l, BlockPos p) { return lad(l, p) || l.getBlockState(p).getCollisionShape(l, p).isEmpty(); }

    static final Set<String> PARTS = Set.of("lightning_rod", "mangrove_fence", "birch_fence", "iron_trapdoor", "white_concrete", "light_gray_concrete", "red_industrial_iron_lamp", "industrial_iron_bars", "waxed_exposed_copper_grate");

    /** {pararrayos en lo alto, piezas de antena sin camino hasta el suelo del edificio}. */
    static int[] roof(Vox v) {
        int n = v.sx * v.sy * v.sz, rods = 0, bad = 0; boolean[] ok = new boolean[n]; var q = new ArrayDeque<int[]>();
        for (int x = 0; x < v.sx; x++) for (int z = 0; z < v.sz; z++) for (int y = 0; y <= v.g + 1; y++) if (!v.empty(x, y, z)) { ok[(y * v.sz + z) * v.sx + x] = true; q.add(new int[]{x, y, z}); }
        while (!q.isEmpty()) { int[] c = q.poll(); for (Direction d : Direction.values()) { int x = c[0] + d.getStepX(), y = c[1] + d.getStepY(), z = c[2] + d.getStepZ(); if (x < 0 || y < 0 || z < 0 || x >= v.sx || y >= v.sy || z >= v.sz) continue; int i = (y * v.sz + z) * v.sx + x; if (ok[i] || v.empty(x, y, z)) continue; ok[i] = true; q.add(new int[]{x, y, z}); } }
        for (int y = v.g + 12; y < v.sy; y++) for (int x = 0; x < v.sx; x++) for (int z = 0; z < v.sz; z++) {
            if (v.empty(x, y, z)) continue;
            BlockState s = v.get(x, y, z); String k = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            if (k.equals("lightning_rod")) rods++;
            if (!ok[(y * v.sz + z) * v.sx + x] && PARTS.contains(k)) bad++;
        }
        return new int[]{rods, bad};
    }
}
