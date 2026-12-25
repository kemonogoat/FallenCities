package com.fallencities.dev;

import com.fallencities.build.*;
import com.fallencities.gen.SeaProbe;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Base submarina entera sin servidor, con la orden «clase com.fallencities.dev.Modulos$X»: Planos repasa miles de semillas; Mundo dibuja la siguiente semilla (desde SEMILLA)
 * y la deja lista para «mar foto»; Otro, la misma girada. Las dos comprueban que el aire no toca el agua y a qué se llega desde la boya.
 */
public final class Modulos {
    static long seed = System.getenv("SEMILLA") == null ? 0 : Long.parseLong(System.getenv("SEMILLA")) - 1;

    public static final class Planos { public static void go() { System.out.println("DEV planos: " + SeaProbe.plans(20000)); } }
    public static final class Mundo { public static void go() throws Exception { seed++; world(37, Direction.NORTH); } }
    public static final class Otro { public static void go() throws Exception { world(31, Direction.from2DDataValue((int) (seed & 3))); } }

    /** Todos los tipos sueltos, con todas las combinaciones de bocas: el aire no toca el agua, nada queda sin waterlogged junto a ella y cuántos salen inundados. */
    public static final class Sueltos { public static void go() {
        for (SeaPods.Kind k : SeaPods.Kind.values()) {
            int bad = 0, half = 0, sunk = 0, n = 0; long first = -1; String one = ""; long t0 = System.nanoTime();
            for (int m = 0; m < 16; m++) for (int e = 0; e < 25; e++, n++) {
                boolean[] p = {(m & 1) != 0, (m & 2) != 0, (m & 4) != 0, (m & 8) != 0};
                Vox v = SeaPods.make(k, p, 1000L * m + e, null);
                int wet = 0;
                for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
                    BlockState b = v.get(x, y, z);
                    if (b == null) continue;
                    if (y == v.g + 2 && b.is(Blocks.WATER)) wet++;
                    boolean touch = false;
                    for (Direction d : Direction.values()) if (d != Direction.DOWN) {
                        int a = x + d.getStepX(), h = y + d.getStepY(), c = z + d.getStepZ();
                        if (a < 0 || c < 0 || a >= v.sx || c >= v.sz) { touch |= !(y > v.g && y < v.g + 4 && Math.abs((a < 0 || a >= v.sx ? z : x) - 15) < 2 && p[c < 0 ? 0 : a >= v.sx ? 1 : c >= v.sz ? 2 : 3]); continue; } // por la boca sigue el túnel
                        BlockState q = h >= v.sy ? null : v.get(a, h, c);
                        touch |= q == null || q.is(Blocks.WATER);
                    }
                    if (!touch) continue;
                    if (b.isAir()) { bad++; one = m + "/" + e + ": " + (x - 15) + "," + (y - v.g) + "," + (z - 15); }
                    else if (b.hasProperty(BlockStateProperties.WATERLOGGED) && !b.getValue(BlockStateProperties.WATERLOGGED)) { half++; if (one.isEmpty()) one = B.key(b) + " " + (x - 15) + "," + (y - v.g) + "," + (z - 15); }
                }
                if (wet > 100 && sunk++ == 0) first = 1000L * m + e;
            }
            System.out.println("DEV sueltos " + k + ": " + n + ", aire junto al agua " + bad + ", sin waterlogged " + half + " [" + one + "], inundados " + sunk + " (el primero, " + first + "), " + (System.nanoTime() - t0) / 1000000 / n + " ms");
        }
    } }

    private static void world(int g, Direction f) throws Exception {
        Vox v = SeaProbe.world(seed, g, f);
        var wet = new ArrayList<String>(); var half = new ArrayList<String>(); int air = 0;
        int top = v.g + SeaProbe.SEA - g; // primera capa por encima del agua
        for (int y = 1; y < top; y++) for (int z = 1; z < v.sz - 1; z++) for (int x = 1; x < v.sx - 1; x++) {
            BlockState b = v.get(x, y, z);
            if (b == null) continue;
            String at = (x - Mar.M) + "," + (y - v.g) + "," + (z - Mar.M) + " " + B.key(b);
            boolean touch = false;
            for (Direction d : Direction.values()) if (d != Direction.DOWN) { BlockState q = v.get(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()); touch |= q != null && q.is(Blocks.WATER); }
            if (!b.isAir()) { if (touch && b.hasProperty(BlockStateProperties.WATERLOGGED) && !b.getValue(BlockStateProperties.WATERLOGGED)) half.add(at); continue; }
            air++;
            if (touch) wet.add(at);
        }
        System.out.println("DEV estanco: aire " + air + ", con agua al lado o encima " + wet.size() + " " + wet.subList(0, Math.min(8, wet.size())) + "; sin waterlogged junto al agua " + half.size() + " " + half.subList(0, Math.min(8, half.size())));
        int lava = 0, cold = 0, magma = 0, bubbles = 0, low = 0;
        for (int y = 1; y < top; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            BlockState b = v.get(x, y, z);
            if (b == null) continue;
            if (b.is(Blocks.MAGMA_BLOCK)) { magma++; if (v.get(x, y + 1, z).is(Blocks.WATER)) bubbles++; }
            if (!b.is(Blocks.LAVA)) continue;
            lava++; if (low == 0) low = y - v.g;
            for (Direction d : Direction.values()) { BlockState q = v.get(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()); if (q == null || !q.is(Blocks.LAVA) && !SeaPods.full(q)) { cold++; break; } }
        }
        System.out.println("DEV foso: lava " + lava + " (la mas honda, " + low + "), sin encerrar " + cold + "; magma " + magma + ", con agua sola encima " + bubbles);
        System.out.println("DEV solape: modelos de Create que se salen de su cubo junto a otro igual o a un bloque entero " + clash(v));
        Mar.set(v);
        // se vacía el agua para «pie»: por ella se nada
        for (int y = 0; y < top; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) { BlockState b = v.get(x, y, z); if (b != null && b.is(Blocks.WATER)) v.set(x, y, z, (BlockState) null); }
    }

    /** Bloques cuyo modelo se mete en la casilla de al lado, por la que asoma, si allí hay otro igual o un bloque entero; el volante de Create, que no tiene modelo JSON, ocupa 3x3. */
    static Map<String, Integer> clash(Vox v) {
        var n = new TreeMap<String, Integer>();
        for (int y = 1; y < v.sy - 1; y++) for (int z = 1; z < v.sz - 1; z++) for (int x = 1; x < v.sx - 1; x++) {
            BlockState b = v.get(x, y, z);
            if (b == null || b.isAir() || b.is(Blocks.WATER)) continue;
            String k = B.key(b);
            if (!BuiltInRegistries.BLOCK.getKey(b.getBlock()).getNamespace().startsWith("create") || k.endsWith("catwalk_stairs")) continue; // los pasamanos continúan a propósito en el peldaño siguiente, y las sillas se meten bajo la mesa
            boolean hit = false;
            if (k.endsWith("flywheel")) {
                boolean ax = B.set(b, "axis", "x") == b;
                for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (i != 0 || j != 0) hit |= whole(v.get(ax ? x : x + i, y + j, ax ? z + i : z));
            } else for (Tex.Box q : Tex.boxes(b)) for (Direction d : Direction.values()) {
                int a = d.getAxis().ordinal();
                if (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? q.b[a] <= 1.005 : q.a[a] >= -.005) continue;
                BlockState o = v.get(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
                hit |= o != null && (o.is(b.getBlock()) || whole(o));
            }
            if (hit) n.merge(k, 1, Integer::sum);
        }
        return n;
    }

    private static boolean whole(BlockState b) { return b != null && !b.isAir() && b.getFluidState().isEmpty() && b.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO); }

    private Modulos() {}
}
