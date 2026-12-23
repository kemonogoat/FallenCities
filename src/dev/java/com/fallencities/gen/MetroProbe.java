package com.fallencities.gen;

import com.fallencities.build.Vox;
import com.fallencities.plan.Halt;
import com.fallencities.plan.Metro;
import com.fallencities.plan.Stand;
import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** ¿Se llega andando desde cada boca hasta los dos andenes? Un paso sube como mucho un bloque. */
public final class MetroProbe {
    public static String walk(Metro m, Metro.Station s) {
        Stand st = null;
        int c = m.alongX ? s.u() >> 4 : m.line >> 4, d = m.alongX ? m.line >> 4 : s.u() >> 4;
        for (Object o : m.city.metroIn(c, d)) if (o instanceof Stand q && q.s() == s) st = q;
        if (st == null) return "sin indice";
        Vox v = MetroStation.of(st, m.city.theme);
        int base = MetroStation.base(st), lo = st.lo();
        StringBuilder sb = new StringBuilder();
        int k = 0;
        for (Halt.Mouth b : s.at().mouths) {
            boolean[] ok = new boolean[v.sx * v.sy * v.sz];
            ArrayDeque<int[]> q = new ArrayDeque<>();
            int r = b.f1() + b.fw() / 2 - s.u() - (b.fw() >= 7 ? 1 : 0) - lo, o = 9 * b.side() + MetroStation.W, y = b.n() + (b.half() ? 2 : 1) - base;
            int[] p = m.alongX ? new int[]{r, y, o} : new int[]{o, y, r};
            if (!stand(v, p[0], p[1], p[2])) sb.append(" boca").append(k).append(" tapada en la entrada;");
            q.add(p); ok[i(v, p)] = true;
            boolean left = false, right = false, hall = false;
            while (!q.isEmpty()) {
                int[] a = q.poll();
                int oo = (m.alongX ? a[2] : a[0]) - MetroStation.W, yy = a[1] + base;
                if (yy == s.at().hall + 1) hall = true;
                if (yy == m.y + 3 && oo > 6 && oo < 10) right = true;
                if (yy == m.y + 3 && oo < -6 && oo > -10) left = true;
                for (Direction f : Direction.Plane.HORIZONTAL) for (int e = 1; e >= -3; e--) {
                    int[] t = {a[0] + f.getStepX(), a[1] + e, a[2] + f.getStepZ()};
                    if (!v.in(t[0], t[1], t[2]) || ok[i(v, t)] || !stand(v, t[0], t[1], t[2])) continue;
                    if (e > 0 && !free(v, a[0], a[1] + 2, a[2])) continue;
                    ok[i(v, t)] = true; q.add(t);
                    break;
                }
            }
            if (!hall) sb.append(" boca").append(k).append(" no llega al vestibulo;"); else if (!left || !right) sb.append(" boca").append(k).append(" anden ").append(left).append('/').append(right).append(';');
            k++;
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    private static int i(Vox v, int[] p) { return (p[1] * v.sz + p[2]) * v.sx + p[0]; }

    private static boolean stand(Vox v, int x, int y, int z) { return free(v, x, y, z) && free(v, x, y + 1, z) && !free(v, x, y - 1, z); }

    private static boolean free(Vox v, int x, int y, int z) {
        BlockState b = v.get(x, y, z);
        if (b == null) return false;
        if (b.isAir() || b.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock || !b.getFluidState().isEmpty()) return true;
        var s = b.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        return s.isEmpty() || s.max(Direction.Axis.Y) < .3;
    }
}
