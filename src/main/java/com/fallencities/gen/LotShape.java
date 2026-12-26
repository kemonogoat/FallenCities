package com.fallencities.gen;

import com.fallencities.build.Vox;
import com.fallencities.plan.Lot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Lo que la arena y la nieve necesitan saber de un edificio, columna a columna. Se saca una vez de su volumen, que pesa mucho más. */
final class LotShape {
    /** Valor de sill en una pared entera. */
    static final byte WALL = 9;
    private static final Map<Lot, LotShape> ALL = Collections.synchronizedMap(new WeakHashMap<>());

    /** Lo que se ha esperado a que se construyan edificios, que no es tiempo del clima. */
    static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder();

    final int sx, sz;
    /** Altura del hueco por el que se entra desde la calle: 0 a ras de suelo, 1 a 3 sobre un antepecho. */
    final byte[] sill;
    /** Último bloque de la columna sobre el suelo de la planta baja, o -99. */
    final short[] top;
    /** ¿Aguanta algo encima ese último bloque? */
    final boolean[] firm;
    /** Entrada principal, en columnas del edificio. */
    final int doorX, doorZ;
    /** Barriles y spawners de abajo: columna, altura, columna. */
    final List<int[]> keep = new ArrayList<>();
    /** Lo más alto del edificio. */
    final int high;

    static LotShape of(Lot l) {
        LotShape s = ALL.get(l);
        if (s == null) { long t = System.nanoTime(); l.vox(); NANOS.add(System.nanoTime() - t); ALL.put(l, s = new LotShape(l)); }
        return s;
    }

    private LotShape(Lot l) {
        Vox v = l.vox();
        sx = v.sx; sz = v.sz;
        sill = new byte[sx * sz]; top = new short[sx * sz]; firm = new boolean[sx * sz];
        int hi = 0;
        for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++) {
            int i = z * sx + x, s = 0, y = v.sy - 1;
            while (s < 4 && !airy(v.get(x, v.g + 1 + s, z))) s++;
            sill[i] = s == 4 ? WALL : (byte) s;
            while (y >= v.g && v.empty(x, y, z)) y--;
            top[i] = y < v.g ? -99 : (short) (y - v.g);
            firm[i] = y >= v.g && height(v.get(x, y, z)) > .9f && !v.get(x, y, z).hasBlockEntity();
            hi = Math.max(hi, top[i]);
        }
        high = hi;
        for (int i : v.tags.keySet()) {
            int x = i % v.sx, y = i / (v.sx * v.sz), z = i % (v.sx * v.sz) / v.sx;
            BlockState b = v.get(x, y, z);
            if (b != null && y > v.g && y < v.g + 12 && (b.is(Blocks.BARREL) || b.is(Blocks.SPAWNER))) keep.add(new int[]{x, y - v.g, z});
        }
        // la puerta más centrada del frente o, si no hay, el paso abierto más centrado
        Direction f = l.front;
        boolean ax = f.getAxis() == Direction.Axis.X;
        int len = ax ? sz : sx, deep = Math.min(9, ax ? sx : sz), bx = ax ? f == Direction.EAST ? sx - 1 : 0 : len / 2, bz = ax ? len / 2 : f == Direction.SOUTH ? sz - 1 : 0;
        double best = 1e9;
        for (int q = 0; q < len; q++) {
            int x = ax ? f == Direction.EAST ? sx - 1 : 0 : q, z = ax ? q : f == Direction.SOUTH ? sz - 1 : 0;
            double c = Math.abs(q - (len - 1) / 2.0);
            for (int d = 0; d < deep; d++, x -= f.getStepX(), z -= f.getStepZ()) {
                boolean door = false;
                for (int y = 1; y < 4 && !door; y++) { BlockState b = v.get(x, v.g + y, z); door = b != null && b.getBlock() instanceof DoorBlock; }
                boolean in = sill[z * sx + x] == 0 && top[z * sx + x] >= 3 && d > 0;
                if (door || in) { double s = c + (door ? 0 : 100); if (s < best) { best = s; bx = x; bz = z; } if (door) break; }
                if (sill[z * sx + x] != 0) break;
            }
        }
        doorX = bx; doorZ = bz;
    }

    private static final Map<BlockState, Float> HEIGHT = new ConcurrentHashMap<>();

    /** Hasta dónde llega lo macizo de un bloque, de 0 a 1 (o más en las vallas). */
    static float height(BlockState s) {
        if (s == null || s.isAir()) return 0;
        return HEIGHT.computeIfAbsent(s, k -> { var c = k.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); return c.isEmpty() ? 0f : (float) c.max(Direction.Axis.Y); });
    }

    private static boolean airy(BlockState s) { return s == null || !(s.getBlock() instanceof DoorBlock) && height(s) < .3f; }
}
