package com.fallencities.gen;

import com.fallencities.build.Duga;
import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Árboles que han crecido dentro de un recinto abandonado. Se reparten seis formas distintas, para no guardar una por árbol. */
final class Forest {
    interface Free { boolean at(int u, int v); }

    /** Intenta n sitios separados entre sí y del borde, donde free lo permita. */
    static void plant(Pieces q, Rand r, Landmarks.Spot s, int n, Free free) {
        int c = Duga.TREE / 2;
        Vox[] shape = new Vox[6];
        java.util.List<int[]> done = new java.util.ArrayList<>();
        next:
        for (int k = 0; k < n; k++) {
            int u = r.i(9, s.W - 10), v = r.i(9, s.D - 10), t = r.i(6);
            if (s.theme == com.fallencities.build.Theme.DRY && k % 3 > 0 || !free.at(u, v)) continue;
            for (int[] o : done) if (Math.hypot(o[0] - u, o[1] - v) < 5) continue next;
            done.add(new int[]{u, v});
            if (shape[t] == null) shape[t] = Duga.tree(s.seed ^ 0x7EE + t, s.theme);
            Vox one = shape[t];
            q.add(u - c, v - c, Duga.TREE, Duga.TREE, 0, Direction.NORTH, () -> one);
        }
    }

    private Forest() {}
}
