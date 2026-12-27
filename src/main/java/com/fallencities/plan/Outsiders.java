package com.fallencities.plan;

import com.fallencities.util.Memo;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Aldeas y demás estructuras ajenas de superficie: solo se quedan si caben enteras fuera de lo planeado. Mirar el centro no basta: una aldea llega a 80 bloques
 * de él, y las de Luki's Grand Capitals los llenan casi todos.
 */
public final class Outsiders {
    /** Terreno que Minecraft amolda alrededor de cada pieza. */
    private static final int SKIRT = 12;

    /** ¿Alguna pieza, con el terreno que amolda, toca algo nuestro? Puede planear carreteras: solo desde los hilos que generan el mundo. */
    public static boolean hits(WorldPlan p, StructureStart s) {
        for (long k : chunks(s, SKIRT)) if (p.tokyoNear(Memo.a(k) * 16 + 8, Memo.b(k) * 16 + 8, 12)) return true; // tampoco las de bajo tierra: asomarían en el geofrente
        if (s.getStructure().step() != GenerationStep.Decoration.SURFACE_STRUCTURES) return false;
        Set<Long> chunks = chunks(s, SKIRT);
        // primero lo que no obliga a planear nada
        for (long k : chunks) if (p.inCity(Memo.a(k) * 16 + 8, Memo.b(k) * 16 + 8, 24)) return true;
        for (long k : chunks) if (touches(p, Memo.a(k), Memo.b(k))) return true;
        return false;
    }

    /** Lo mismo que WorldPlan.reserved, con márgenes justos: aquel mira el centro de una estructura de la que no se sabe el tamaño, y con él se perderían aldeas que sí caben. */
    private static boolean touches(WorldPlan p, int cx, int cz) {
        int x = cx * 16 + 8, z = cz * 16 + 8;
        City c = p.cityNear(x, z, City.BLEND);
        if (c != null && Math.abs(c.shift(x, z)) >= 1) return true; // el campo de alrededor sube o baja: las casas quedarían enterradas o en el aire
        for (Road r : p.roadsNear(x, z, 32)) if (r.near(cx, cz, 0) || r.near(cx, cz, 1)) return true;
        if (!p.railsNear(x, z, 24).isEmpty() || p.dams.near(x, z, 24) != null || p.plants.near(x, z, 24) || p.landmarks.near(x, z, 24) || p.landmarks.pit(x, z)) return true;
        Convoy t = p.convoyNear(x, z);
        if (t != null && Math.abs(t.v(x, z)) < 24 && t.u(x, z) > t.from - 24 && t.u(x, z) < t.to + 24) return true;
        if (p.bunkers.spotNear(x, z, 8) || !p.quarries.near(x, z, 24).isEmpty() || p.farms.near(x, z, 56) != null) return true;
        Mast m = p.mastNear(x, z);
        return m != null && Math.max(Math.abs(x - m.x()), Math.abs(z - m.z())) < 32;
    }

    /** Chunks que tocan sus piezas, ampliadas en m bloques. */
    public static Set<Long> chunks(StructureStart s, int m) {
        Set<Long> l = new LinkedHashSet<>();
        for (StructurePiece q : s.getPieces()) {
            BoundingBox b = q.getBoundingBox();
            for (int z = b.minZ() - m >> 4; z <= b.maxZ() + m >> 4; z++) for (int x = b.minX() - m >> 4; x <= b.maxX() + m >> 4; x++) l.add(Memo.key(x, z));
        }
        return l;
    }

    private Outsiders() {}
}
