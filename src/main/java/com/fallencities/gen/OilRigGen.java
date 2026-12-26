package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.OilRig;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.Direction;

/** Plataforma petrolífera: el volumen llega hasta poco más abajo de la superficie y de ahí siguen las patas, los pilotes y el pozo hasta el fondo. */
final class OilRigGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        for (int[] q : OilRig.LEGS) {
            sink(w, s, l, q[0], q[1], OilRig.LEG, 0, OilRig.LEG_MIX);
            sink(w, s, l, q[0] - 3, q[1] - 3, OilRig.LEG + 6, 5, "smooth_stone*3,andesite*2,mossy_cobblestone"); // zapata
        }
        for (int[] q : OilRig.PILES) sink(w, s, l, q[0], q[1], 2, 0, OilRig.LEG_MIX);
        for (int[] q : OilRig.WELLS) sink(w, s, l, q[0], q[1], 2, 0, OilRig.WELL_MIX);
        pieces(s).draw(w);
    }

    /** La plataforma y, amarrado junto al embarcadero, el hidroavión de su relevo. */
    private static Pieces pieces(Landmarks.Spot s) {
        return Pieces.of(s, q -> {
            q.add(0, 0, OilRig.S, OilRig.S, 0, Direction.NORTH, () -> OilRig.make(s.seed, s.theme));
            Bays.add(q.bays, s, com.fallencities.Vehicles.SEA, 1, 106, 26, 138, 14, Direction.WEST, 6, false, s.sea - 1);
        });
    }

    static java.util.List<Bays.Bay> bays(Landmarks.Spot s) { return pieces(s).bays; }

    /** Macizo cuadrado de n de lado desde 6 bajo el fondo; tall = cuánto sube sobre el fondo, 0 = hasta el volumen. */
    private static void sink(W w, Landmarks.Spot s, Outskirts.Land l, int u, int v, int n, int tall, String mix) {
        B.Mix m = B.mix(mix);
        int top = s.g - OilRig.G - 1;
        for (int a = 0; a < n; a++) for (int b = 0; b < n; b++) {
            int[] q = s.world(u + a, v + b);
            if (!w.in(q[0], q[1])) continue;
            int t = l.top(q[0], q[1]);
            for (int y = t - 6; y <= (tall == 0 ? top : Math.min(top, t + tall)); y++) w.set(q[0], y, q[1], m.at(s.seed, q[0], y, q[1]));
        }
    }

    private OilRigGen() {}
}
