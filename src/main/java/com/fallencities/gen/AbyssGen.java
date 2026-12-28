package com.fallencities.gen;

import com.fallencities.build.Abyss;
import com.fallencities.build.B;
import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Pozo sin fondo: vacía el tubo de arriba abajo, lecho incluido, sella la roca de alrededor y coloca la rampa y la obra. */
final class AbyssGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l) {
        double far = Math.hypot(Math.max(0, Math.max(w.x0 - s.x, s.x - w.x0 - 15)), Math.max(0, Math.max(w.z0 - s.z, s.z - w.z0 - 15)));
        if (far > Abyss.S / 2. + 24) return;
        CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | CityGen.UNDER | BunkerGen.DEEP); // una geoda o un fósil de al lado quedarían colgando
        if (s.x0 <= w.x0 + 15 && s.x0 + s.sizeX() > w.x0 && s.z0 <= w.z0 + 15 && s.z0 + s.sizeZ() > w.z0) pit(w, s, l);
        AbyssTentacles.run(w, s); // encima de todo, y algunos salen del recinto
    }

    private static void pit(W w, Landmarks.Spot s, Outskirts.Land l) {
        Vox v;
        synchronized (s) {
            if (s.cache == null) s.cache = Abyss.make(s.seed, s.g - w.min).facing(s.front);
            v = (Vox) s.cache;
        }
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] p = s.local(x, z);
            if (p[0] < 0 || p[1] < 0 || p[0] >= s.W || p[1] >= s.D) continue;
            double r = Abyss.radius(p[0], p[1]);
            if (r < Abyss.R) shaft(w, l, x, z); else if (r < Abyss.OUT + 4) seal(w, x, z, s.g, r < Abyss.OUT + 1.5);
        }
        LandmarkGen.blit(w, v, s.x0, s.g, s.z0);
    }

    /** Vacía la columna en la propia sección; solo el último bloque pasa por el chunk, que así repasa sus alturas una vez. */
    private static void shaft(W w, Outskirts.Land l, int x, int z) {
        int t = l.top(x, z);
        w.pierce(x, z);
        for (int y = w.min + 1; y < t; y++) {
            LevelChunkSection q = w.chunk.getSection(w.chunk.getSectionIndex(y));
            BlockState b = q.getBlockState(x & 15, y & 15, z & 15);
            if (b.isAir()) continue;
            if (b.hasBlockEntity()) w.set(x, y, z, B.AIR); else q.setBlockState(x & 15, y & 15, z & 15, B.AIR, false);
        }
        l.clear(x, z, t);
        l.top[(z & 15) << 4 | x & 15] = w.min;
    }

    /** Ni agua ni lava detrás de la pared; pegado al tubo, tampoco cuevas. */
    private static void seal(W w, int x, int z, int g, boolean all) {
        for (int y = w.min + 5; y < g; y++) {
            BlockState b = w.get(x, y, z);
            if (!b.getFluidState().isEmpty() || all && (b.isAir() || !b.blocksMotion() || b.getBlock() instanceof net.minecraft.world.level.block.FallingBlock)) w.set(x, y, z, y < 0 ? "deepslate" : "stone");
        }
    }

    private AbyssGen() {}
}
