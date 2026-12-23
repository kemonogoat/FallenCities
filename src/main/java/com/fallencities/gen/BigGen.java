package com.fallencities.gen;

import com.fallencities.Struct;
import com.fallencities.build.B;
import com.fallencities.plan.Big;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Dibuja los recintos grandes de las metrópolis (plan/Big): la explanada, columna a columna, y las piezas del edificio. El solar llega ya llano y despejado a la cota de cada columna. */
public final class BigGen {
    /** Para medir: tiempo y chunks. */
    public static final AtomicLong NANOS = new AtomicLong(), CHUNKS = new AtomicLong();
    private static final String FLAGS = "polished_andesite*12,andesite*5,stone_bricks*2,cracked_stone_bricks,cobblestone";

    static void run(W w, Big b) {
        long t = System.nanoTime();
        var old = w.struct;
        w.struct = b.type;
        for (int z = Math.max(w.z0, b.z0); z <= Math.min(w.z0 + 15, b.z1); z++) for (int x = Math.max(w.x0, b.x0); x <= Math.min(w.x0 + 15, b.x1); x++) yard(w, b, x, z);
        for (Big.Part p : b.parts) if (p.x0 < w.x0 + 16 && p.x1 >= w.x0 && p.z0 < w.z0 + 16 && p.z1 >= w.z0) LandmarkGen.blit(w, p.vox(), p.x0, p.y, p.z0);
        w.struct = old;
        NANOS.addAndGet(System.nanoTime() - t); CHUNKS.incrementAndGet();
    }

    private static void yard(W w, Big b, int x, int z) {
        int y = b.y(x, z);
        long s = b.seed;
        double wear = Noise.fbm(s ^ 0x71, x * .06, z * .06);
        boolean step = !b.body(x, z) && (x > b.x0 && b.y(x - 1, z) > y || x < b.x1 && b.y(x + 1, z) > y || z > b.z0 && b.y(x, z - 1) > y || z < b.z1 && b.y(x, z + 1) > y);
        BlockState c;
        if (b.type == Struct.MALL) {
            boolean turn = b.front.getAxis() == Direction.Axis.X;
            int a = turn ? z - b.z0 : x - b.x0, o = b.out(x, z) % 18;
            boolean line = a % 4 == 0 && (o < 7 || o > 12) && !b.body(x, z);
            c = line && Rand.at(s, x, z) < .8 ? B.s("white_concrete") : B.mix(CityGen.ASPHALT[wear > .6 ? 1 : 0]).at(s, x, y, z);
        } else {
            boolean lawn = b.type == Struct.EIFFEL && Math.floorMod(x - (b.bx0 + b.bx1 >> 1) + 3, 25) > 6 && Math.floorMod(z - (b.bz0 + b.bz1 >> 1) + 3, 25) > 6;
            if (lawn || wear > .66 && Rand.at(s, x, z) < .6) { if (step) w.set(x, y + 1, z, "mossy_cobblestone_slab"); return; } // se queda el césped del solar
            c = B.mix(FLAGS).at(s, x, y, z);
        }
        w.set(x, y, z, c);
        w.set(x, y + 1, z, step ? B.s("andesite_slab") : B.AIR);
        if (!step) w.set(x, y + 2, z, B.AIR);
    }

    private BigGen() {}
}
